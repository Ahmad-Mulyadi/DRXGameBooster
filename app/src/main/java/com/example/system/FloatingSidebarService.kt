package com.example.system

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.content.res.Configuration
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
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
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator
import android.widget.FrameLayout
import android.widget.LinearLayout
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
import com.example.data.model.FloatingAppShortcut
import com.example.data.model.GamingProfile
import com.example.data.model.VoicePreset
import com.example.data.prefs.DrxPreferences
import com.example.data.prefs.DrxUserPrefs
import com.example.ui.screens.ToolRoutes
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
    const val NOTIF_ID = 7001
    const val ACTION_START = "com.derrex.gameturbo.ACTION_START_SIDEBAR"
    const val ACTION_STOP = "com.derrex.gameturbo.ACTION_STOP_SIDEBAR"
    const val ACTION_REFRESH_STYLE = "com.derrex.gameturbo.ACTION_REFRESH_SIDEBAR"
    const val ACTION_SHOW_HUD = "com.derrex.gameturbo.ACTION_SHOW_HUD"
    const val ACTION_HIDE_HUD = "com.derrex.gameturbo.ACTION_HIDE_HUD"
    const val ACTION_HOST_BACKGROUND = "com.derrex.gameturbo.ACTION_HOST_BACKGROUND"
    const val ACTION_GAME_FOREGROUND = "com.derrex.gameturbo.ACTION_GAME_FOREGROUND"
    const val EXTRA_LAUNCHED_GAME_PKG = "extra_launched_game_pkg"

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

  private var handleView: LinearLayout? = null
  private var handleLayoutParams: WindowManager.LayoutParams? = null
  private var panelBackdrop: FrameLayout? = null
  private var panelBindings: ControlIsland2Bindings? = null

  private var activeTab = Island2Tab.PERFORMANCE
  private var isExpanded = false
  @Volatile private var isHudVisible = true
  @Volatile private var explicitStopRequested = false
  @Volatile private var hostAppForeground = false
  @Volatile private var suppressHandleVisibilityForScreenshot = false
  private var restoreHandleRunnable: Runnable? = null
  private var screenshotRestoreJob: Job? = null
  @Volatile private var currentPrefs = DrxUserPrefs()
  @Volatile private var cachedShortcuts: List<FloatingAppShortcut> = emptyList()
  @Volatile private var cachedGames: List<GameEntity> = emptyList()

  private var timerRunning = false
  private var elapsedSeconds = 0L
  private var timerRunStartElapsedMs = 0L
  private var timerAccumulatedMs = 0L
  private var activeVoicePreset = VoicePreset.NORMAL
  private var isVoicePreviewRunning = false
  private var pollCycleCount = 0

  private var launchedGamePkg: String? = null
  private var activeGameLaunchedAtMs: Long = 0L
  private var lastForegroundPkg: String? = null
  private var monitorSinceMs: Long = 0L
  private var suppressAutoCloseUntilElapsedMs: Long = 0L
  private var hasEnteredExternalApp: Boolean = false
  private var leftGameTicks: Int = 0

  private val handler = Handler(Looper.getMainLooper())
  private val autoHideRunnable =
    Runnable {
      if (!isExpanded && isHudVisible && currentPrefs.floatingAutoHide) {
        handleView?.animate()?.alpha(0.30f)?.setDuration(260L)?.start()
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

          applyHudVisibilityDecision()

          if (isRunning && isHudVisible && !isExpanded && !suppressHandleVisibilityForScreenshot) {
            val h = handleView
            if (h == null || !h.isAttachedToWindow) {
              if (Settings.canDrawOverlays(this@FloatingSidebarService)) {
                FloatingOverlayStatusTracker.updateStatus(
                  FloatingOverlayStatus.RECOVERING,
                  "Re-attaching overlay edge handle",
                  isRecovery = true,
                )
                handleView = null
                attachEdgeHandle()
              } else {
                FloatingOverlayStatusTracker.updateStatus(
                  FloatingOverlayStatus.PERMISSION_REQUIRED,
                  "Overlay permission revoked",
                )
              }
            }
          }

          val recState = ScreenRecorderStateHolder.state.value
          val monActive = currentPrefs.deviceMonitoringActive
          val needsFastRefresh =
            (isHudVisible && isExpanded) ||
              (isHudVisible && miniWindowManager.isLiveHudShowing && monActive) ||
              recState.isRecording ||
              recState.countdownRemainingSec > 0 ||
              timerRunning
          if (needsFastRefresh || (isHudVisible && monActive && pollCycleCount % 2 == 0)) {
            updateLiveMetrics()
            miniWindowManager.updateLiveMetrics()
          }
          checkForegroundAutoClose()
        } catch (_: Throwable) {
        }
        if (isRunning) {
          val profileMs = currentPrefs.quickOverlayProfile.pollingIntervalMs
          val rec = ScreenRecorderStateHolder.state.value
          val delayMs =
            if (rec.isRecording || rec.countdownRemainingSec > 0 || timerRunning) {
              minOf(1000L, profileMs)
            } else {
              profileMs
            }
          handler.postDelayed(this, delayMs)
        }
      }
    }

  private fun applyHudVisibilityDecision() {
    if (explicitStopRequested || !isRunning) return

    val hasOverlayPerm = Settings.canDrawOverlays(this)
    val hasUsagePerm = tweaksManager.hasUsageStatsPermission()
    val fgPkg =
      if (hasUsagePerm) {
        tweaksManager.detectCurrentForegroundPackage(
          minTimestampMs = monitorSinceMs,
          previousForegroundPkg = lastForegroundPkg,
        )
      } else {
        null
      }
    if (fgPkg != null) {
      lastForegroundPkg = fgPkg
      if (fgPkg != packageName) {
        hostAppForeground = false
      }
    }

    val effectiveFgPkg =
      if (hostAppForeground && (fgPkg == null || fgPkg == packageName)) {
        packageName
      } else {
        fgPkg
      }

    val knownGames =
      buildSet {
        cachedGames.forEach { add(it.packageName) }
        launchedGamePkg?.let { add(it) }
      }

    val decision =
      FloatingHudVisibilityController.evaluate(
        HudVisibilityInput(
          hasOverlayPermission = hasOverlayPerm,
          floatingSidebarEnabled = currentPrefs.floatingSidebarEnabled,
          floatingAutoGameControlEnabled = currentPrefs.floatingAutoGameControlEnabled,
          floatingAutoCloseOnExit = currentPrefs.floatingAutoCloseOnExit,
          foregroundPackage = effectiveFgPkg,
          ownPackage = packageName,
          knownGamePackages = knownGames,
          activeLaunchedGamePackage = launchedGamePkg,
          launchedAtMs = activeGameLaunchedAtMs,
          nowMs = System.currentTimeMillis(),
          hasUsageAccess = hasUsagePerm,
        )
      )

    when (decision) {
      HudVisibilityDecision.STOP_PERMISSION_REVOKED -> {
        performExplicitStop("SYSTEM_ALERT_WINDOW permission revoked", status = FloatingOverlayStatus.PERMISSION_REQUIRED)
      }
      HudVisibilityDecision.KEEP_HOLD -> {
        // Hold current visibility state (e.g., com.android.systemui or launch grace window).
      }
      HudVisibilityDecision.SHOW_HUD -> {
        if (effectiveFgPkg != null && knownGames.contains(effectiveFgPkg) && launchedGamePkg != effectiveFgPkg) {
          launchedGamePkg = effectiveFgPkg
        }
        showOverlaySurfaces(reason = effectiveFgPkg ?: "active")
      }
      HudVisibilityDecision.HIDE_HUD -> {
        // Hide overlay views cleanly WITHOUT disabling floatingSidebarEnabled or stopping service.
        hideOverlaySurfaces(reason = effectiveFgPkg ?: "non_game")
      }
    }
  }

  private fun showOverlaySurfaces(reason: String) {
    val changed = !isHudVisible
    isHudVisible = true
    if (Settings.canDrawOverlays(this) && (handleView == null || handleView?.isAttachedToWindow == false)) {
      attachEdgeHandle()
    }
    if (!isExpanded && !suppressHandleVisibilityForScreenshot) {
      handleView?.visibility = View.VISIBLE
      scheduleAutoHide()
    }
    if (isExpanded) {
      panelBackdrop?.visibility = View.VISIBLE
    }
    miniWindowManager.setAllWindowsVisible(true)
    if (changed) {
      FloatingOverlayStatusTracker.updateStatus(
        FloatingOverlayStatus.RUNNING,
        "Floating HUD shown ($reason)",
      )
    }
  }

  private fun hideOverlaySurfaces(reason: String) {
    if (!isHudVisible && handleView?.visibility == View.GONE && panelBackdrop == null) return
    val changed = isHudVisible
    isHudVisible = false
    handler.removeCallbacks(autoHideRunnable)
    if (isExpanded) {
      collapseControlCenter(immediate = true, keepHandleHidden = true)
    }
    handleView?.animate()?.cancel()
    handleView?.visibility = View.GONE
    miniWindowManager.setAllWindowsVisible(false)
    if (changed) {
      FloatingOverlayStatusTracker.logEvent("Floating HUD paused/hidden ($reason); service stays ready")
    }
  }

  private fun checkForegroundAutoClose() {
    if (!currentPrefs.floatingAutoCloseOnExit) return
    if (SystemClock.elapsedRealtime() < suppressAutoCloseUntilElapsedMs) return
    if (!tweaksManager.hasUsageStatsPermission()) return
    val fgPkg = tweaksManager.detectRecentForegroundPackage(15_000L, monitorSinceMs) ?: return
    if (fgPkg == "com.android.systemui") return

    if (fgPkg != packageName) {
      hasEnteredExternalApp = true
      val targetGame = launchedGamePkg
      if (targetGame != null) {
        if (fgPkg == targetGame) {
          leftGameTicks = 0
        } else {
          leftGameTicks++
          if (leftGameTicks >= 3) {
            autoDismissFloatingControlCenter()
          }
        }
      }
    } else if (hasEnteredExternalApp) {
      autoDismissFloatingControlCenter()
    }
  }

  private fun autoDismissFloatingControlCenter() {
    performExplicitStop("Auto-closed on exit (user enabled autoCloseOnExit)")
  }

  private fun performExplicitStop(
    reason: String,
    status: FloatingOverlayStatus = FloatingOverlayStatus.STOPPED,
  ) {
    explicitStopRequested = true
    isRunning = false
    isHudVisible = false
    hostAppForeground = false
    launchedGamePkg = null
    activeGameLaunchedAtMs = 0L
    suppressHandleVisibilityForScreenshot = false
    handler.removeCallbacks(ticker)
    handler.removeCallbacks(autoHideRunnable)
    restoreHandleRunnable?.let { handler.removeCallbacks(it) }
    screenshotRestoreJob?.cancel()
    collapseControlCenter(immediate = true, keepHandleHidden = true)
    removeEdgeHandle()
    miniWindowManager.dismissAll()
    FloatingOverlayStatusTracker.updateStatus(status, reason)
    serviceScope.launch {
      withContext(NonCancellable) {
        runCatching { prefs.setFloatingEnabled(false) }
      }
      stopSelf()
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
    FloatingOverlayStatusTracker.refreshBatteryOptimization(this)
    FloatingOverlayStatusTracker.updateStatus(FloatingOverlayStatus.INITIALIZING, "Service created")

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
      startForegroundNotification()
    } catch (t: Throwable) {
      FloatingOverlayStatusTracker.updateStatus(
        FloatingOverlayStatus.UNSUPPORTED,
        "Foreground start failed: ${t.message}",
      )
      stopSelf()
    }
  }

  override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
    when (intent?.action) {
      ACTION_STOP -> {
        performExplicitStop("Stopped by user")
        return START_NOT_STICKY
      }
      ACTION_REFRESH_STYLE -> {
        serviceScope.launch {
          applyStoredPreferences()
          applyHudVisibilityDecision()
        }
        return START_STICKY
      }
      ACTION_SHOW_HUD -> {
        hostAppForeground = false
        explicitStopRequested = false
        if (Settings.canDrawOverlays(this)) {
          showOverlaySurfaces("explicit_show")
        }
        return START_STICKY
      }
      ACTION_HIDE_HUD -> {
        hostAppForeground = true
        hideOverlaySurfaces("host_app_foreground")
        return START_STICKY
      }
      ACTION_HOST_BACKGROUND -> {
        hostAppForeground = false
        if (isRunning && !explicitStopRequested) {
          applyHudVisibilityDecision()
        }
        return START_STICKY
      }
      ACTION_GAME_FOREGROUND -> {
        hostAppForeground = false
        explicitStopRequested = false
        val fgGame = intent.getStringExtra(EXTRA_LAUNCHED_GAME_PKG)?.takeIf { it.isNotBlank() }
        if (fgGame != null) {
          launchedGamePkg = fgGame
          activeGameLaunchedAtMs = System.currentTimeMillis()
          monitorSinceMs = activeGameLaunchedAtMs
          hasEnteredExternalApp = false
          leftGameTicks = 0
        }
        if (Settings.canDrawOverlays(this)) {
          isRunning = true
          telemetryMonitor.startFpsMonitoring()
          serviceScope.launch {
            applyStoredPreferences()
            showOverlaySurfaces(fgGame ?: "game_foreground")
            if (isExpanded) refreshGamesTabList()
          }
          handler.removeCallbacks(ticker)
          handler.post(ticker)
        }
        return START_STICKY
      }
    }

    if (!Settings.canDrawOverlays(this)) {
      FloatingOverlayStatusTracker.updateStatus(
        FloatingOverlayStatus.PERMISSION_REQUIRED,
        "SYSTEM_ALERT_WINDOW not granted",
      )
      serviceScope.launch { prefs.setFloatingEnabled(false) }
      stopSelf()
      return START_NOT_STICKY
    }

    explicitStopRequested = false
    FloatingOverlayStatusTracker.refreshBatteryOptimization(this)

    val extraGame = intent?.getStringExtra(EXTRA_LAUNCHED_GAME_PKG)?.takeIf { it.isNotBlank() }
    if (extraGame != null) {
      launchedGamePkg = extraGame
      activeGameLaunchedAtMs = System.currentTimeMillis()
      monitorSinceMs = activeGameLaunchedAtMs
      hasEnteredExternalApp = false
      leftGameTicks = 0
    } else if (intent?.action == ACTION_START || !isRunning) {
      launchedGamePkg = null
      activeGameLaunchedAtMs = 0L
      monitorSinceMs = System.currentTimeMillis()
      hasEnteredExternalApp = false
      leftGameTicks = 0
    }

    isRunning = true
    telemetryMonitor.startFpsMonitoring()
    serviceScope.launch {
      applyStoredPreferences()
      if (intent == null && !currentPrefs.floatingSidebarEnabled) {
        performExplicitStop("Sticky restart skipped (disabled in preferences)")
        return@launch
      }
      if (handleView == null || handleView?.isAttachedToWindow == false) {
        attachEdgeHandle()
      }
      applyHudVisibilityDecision()
    }
    handler.removeCallbacks(ticker)
    handler.post(ticker)
    return START_STICKY
  }

  override fun onConfigurationChanged(newConfig: Configuration) {
    super.onConfigurationChanged(newConfig)
    FloatingOverlayStatusTracker.logEvent("Orientation/config changed (${newConfig.orientation})")
    val edge = handleView
    val lp = handleLayoutParams
    if (edge != null && lp != null) {
      val maxY = (resources.displayMetrics.heightPixels - dp(110)).coerceAtLeast(100)
      lp.y = lp.y.coerceIn(60, maxY)
      safeUpdateViewLayout(edge, lp)
    }
    if (isExpanded && isHudVisible) {
      val preservedTab = activeTab
      collapseControlCenter(immediate = true, keepHandleHidden = true)
      handler.postDelayed(
        {
          if (isRunning && isHudVisible) {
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
    if (!explicitStopRequested && currentPrefs.floatingSidebarEnabled && !currentPrefs.floatingAutoCloseOnExit) {
      FloatingOverlayStatusTracker.logEvent("App task removed from Recents; keeping persistent HUD")
      if (Settings.canDrawOverlays(this) && handleView?.isAttachedToWindow == false) {
        handleView = null
        attachEdgeHandle()
      }
      applyHudVisibilityDecision()
    }
  }

  private suspend fun applyStoredPreferences() {
    val p = runCatching { prefs.prefsFlow.first() }.getOrDefault(currentPrefs)
    val sideChanged = currentPrefs.floatingEdgeSide != p.floatingEdgeSide
    currentPrefs = p
    miniWindowManager.animationsEnabled = p.animationsEnabled
    if (p.deviceMonitoringActive) telemetryMonitor.startFpsMonitoring() else telemetryMonitor.stopFpsMonitoring()

    serviceScope.launch(Dispatchers.IO) {
      runCatching {
        cachedShortcuts = tweaksManager.resolveFloatingAppShortcuts(p.floatingPinnedApps)
        cachedGames = repository.allGames.first()
      }
    }

    if (sideChanged && handleView != null) {
      removeEdgeHandle()
      attachEdgeHandle()
    } else {
      updateEdgeHandleVisuals()
    }

    if (isExpanded) {
      panelBindings?.mainCard?.alpha = p.floatingAlpha
      panelBindings?.dockContainer?.alpha = p.floatingAlpha
      updateLiveMetrics()
    }

    val isIndo = p.language.code == "id"
    if (p.hudOverlayEnabled && Settings.canDrawOverlays(this)) {
      if (!miniWindowManager.isLiveHudShowing) {
        miniWindowManager.showLiveHud(
          mode = p.hudMode,
          isIndo = isIndo,
          x = p.hudPosX,
          y = p.hudPosY,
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
      miniWindowManager.setHudOverlayVisible(isHudVisible)
    } else if (!p.hudOverlayEnabled && miniWindowManager.isLiveHudShowing) {
      miniWindowManager.dismissLiveHud(notifyCallback = false)
    }
  }

  private fun attachEdgeHandle() {
    if (handleView?.isAttachedToWindow == true) return
    val overlayType = overlayWindowType()
    val isRight = currentPrefs.floatingEdgeSide == 1
    val params =
      WindowManager.LayoutParams(
        WindowManager.LayoutParams.WRAP_CONTENT,
        WindowManager.LayoutParams.WRAP_CONTENT,
        overlayType,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
        PixelFormat.TRANSLUCENT,
      ).apply {
        gravity = Gravity.TOP or (if (isRight) Gravity.END else Gravity.START)
        x = 0
        y = currentPrefs.floatingPosY.coerceIn(80, (resources.displayMetrics.heightPixels - dp(120)).coerceAtLeast(100))
      }
    handleLayoutParams = params

    val handleBg =
      GradientDrawable().apply {
        setColor("#EB080C14".toColorInt())
        setStroke(1, "#5522D3EE".toColorInt())
        val r = dp(16).toFloat()
        cornerRadii =
          if (isRight) floatArrayOf(r, r, 0f, 0f, 0f, 0f, r, r)
          else floatArrayOf(0f, 0f, r, r, r, r, 0f, 0f)
      }

    val strip =
      View(this).apply {
        background =
          GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf("#DCE4EF".toColorInt(), "#22D3EE".toColorInt(), "#1677FF".toColorInt()),
          ).apply { cornerRadius = dp(4).toFloat() }
        layoutParams = LinearLayout.LayoutParams(dp(4), dp(48))
      }

    val edgeContainer =
      LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER
        background = handleBg
        alpha = currentPrefs.floatingHandleAlpha
        minimumWidth = dp(currentPrefs.floatingHandleThicknessDp.coerceIn(8, 24))
        visibility = if (isHudVisible && !isExpanded && !suppressHandleVisibilityForScreenshot) View.VISIBLE else View.GONE
        setPadding(dp(4), dp(14), dp(4), dp(14))
        addView(strip)
      }

    var downX = 0f
    var downY = 0f
    var startParamY = 0
    var isVerticalDrag = false
    var longPressTriggered = false
    val longPressRunnable =
      Runnable {
        longPressTriggered = true
        isVerticalDrag = true
        triggerHaptic(32L)
        edgeContainer.animate().scaleY(1.15f).alpha(1f).setDuration(120L).start()
      }

    @Suppress("ClickableViewAccessibility")
    edgeContainer.setOnTouchListener { _, ev ->
      when (ev.action) {
        MotionEvent.ACTION_DOWN -> {
          handler.removeCallbacks(autoHideRunnable)
          edgeContainer.animate().alpha(1f).setDuration(100L).start()
          downX = ev.rawX
          downY = ev.rawY
          startParamY = params.y
          isVerticalDrag = false
          longPressTriggered = false
          handler.postDelayed(longPressRunnable, 300L)
          true
        }
        MotionEvent.ACTION_MOVE -> {
          val dx = ev.rawX - downX
          val dy = ev.rawY - downY
          if (!longPressTriggered && (abs(dx) > dp(10) || abs(dy) > dp(10))) {
            handler.removeCallbacks(longPressRunnable)
          }
          if (isVerticalDrag) {
            val maxY = (resources.displayMetrics.heightPixels - dp(110)).coerceAtLeast(100)
            params.y = (startParamY + dy.safeRoundToInt()).coerceIn(60, maxY)
            safeUpdateViewLayout(edgeContainer, params)
          }
          true
        }
        MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
          handler.removeCallbacks(longPressRunnable)
          edgeContainer.animate().scaleY(1f).setDuration(120L).start()
          val dx = ev.rawX - downX
          val dy = ev.rawY - downY
          val sens = currentPrefs.floatingSwipeSensitivity.sanitizeFinite(1f).coerceIn(0.4f, 2.5f)
          val swipeThresh = dp((34f / sens).safeRoundToInt(34).coerceIn(20, 64))

          if (isVerticalDrag) {
            serviceScope.launch { prefs.setFloatingPosition(0, params.y) }
            scheduleAutoHide()
          } else {
            val inwardSwipe = if (isRight) dx < -swipeThresh else dx > swipeThresh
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

    handleView = edgeContainer
    if (!safeAddView(edgeContainer, params)) {
      handleView = null
      FloatingOverlayStatusTracker.updateStatus(
        FloatingOverlayStatus.PERMISSION_REQUIRED,
        "WindowManager rejected overlay handle",
      )
      return
    }
    FloatingOverlayStatusTracker.updateStatus(FloatingOverlayStatus.RUNNING, "Edge handle active")
    scheduleAutoHide()
  }

  private fun updateEdgeHandleVisuals() {
    val edge = handleView ?: return
    val lp = handleLayoutParams ?: return
    edge.minimumWidth = dp(currentPrefs.floatingHandleThicknessDp.coerceIn(8, 24))
    edge.alpha = currentPrefs.floatingHandleAlpha.sanitizeFinite(0.85f).coerceIn(0.15f, 1f)
    lp.y = currentPrefs.floatingPosY.coerceIn(60, (resources.displayMetrics.heightPixels - dp(110)).coerceAtLeast(100))
    safeUpdateViewLayout(edge, lp)
    scheduleAutoHide()
  }

  private fun removeEdgeHandle() {
    handleView?.let {
      it.animate().cancel()
      safeRemoveView(it)
    }
    handleView = null
  }

  private fun scheduleAutoHide() {
    handler.removeCallbacks(autoHideRunnable)
    if (currentPrefs.floatingAutoHide && isHudVisible && !isExpanded && !suppressHandleVisibilityForScreenshot) {
      handler.postDelayed(autoHideRunnable, 3400L)
    }
  }

  private fun expandControlCenter() {
    if (isExpanded || !isHudVisible || !Settings.canDrawOverlays(this)) return
    isExpanded = true
    handler.removeCallbacks(autoHideRunnable)
    handleView?.visibility = View.GONE

    val isRight = currentPrefs.floatingEdgeSide == 1
    val shortcuts =
      cachedShortcuts.ifEmpty { tweaksManager.resolveFloatingAppShortcuts(currentPrefs.floatingPinnedApps) }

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
    panelBindings = bindings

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

    val winParams =
      WindowManager.LayoutParams(
        WindowManager.LayoutParams.MATCH_PARENT,
        WindowManager.LayoutParams.MATCH_PARENT,
        overlayWindowType(),
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
        PixelFormat.TRANSLUCENT,
      )

    panelBackdrop = backdrop
    if (!safeAddView(backdrop, winParams)) {
      isExpanded = false
      panelBackdrop = null
      panelBindings = null
      if (isHudVisible) handleView?.visibility = View.VISIBLE
      return
    }

    refreshGamesTabList()
    updateLiveMetrics()

    if (currentPrefs.animationsEnabled) {
      val slideOffset = if (isRight) dp(72).toFloat() else -dp(72).toFloat()
      bindings.rootAssembly.translationX = slideOffset
      bindings.rootAssembly.alpha = 0f
      backdrop.animate().alpha(1f).setDuration(170L).start()
      bindings.rootAssembly.animate()
        .translationX(0f)
        .alpha(1f)
        .setDuration(240L)
        .setInterpolator(OvershootInterpolator(0.55f))
        .start()
    } else {
      backdrop.alpha = 1f
      bindings.rootAssembly.translationX = 0f
      bindings.rootAssembly.alpha = 1f
    }
  }

  private fun rebuildControlCenterInPlace() {
    if (!isExpanded || !isHudVisible) return
    val preservedTab = activeTab
    collapseControlCenter(immediate = true, keepHandleHidden = true)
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
        panelBindings?.let { b ->
          DrxControlIsland2Builder.applySelectedTab(
            context = this,
            bindings = b,
            activeTab = tab,
            animationsEnabled = currentPrefs.animationsEnabled,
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
          panelBindings?.feedbackLine?.text =
            if (isIndo) "${profile.name} diterapkan (${report.actionsApplied.size} aksi)"
            else "${profile.name} active (${report.actionsApplied.size} tweaks)"
          updateLiveMetrics()
        }
      },
      onLaunchShortcut = { app ->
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
            if (pkg != null) {
              collapseControlCenter()
              tweaksManager.launchAppFreeformOrShortcut(pkg, tryFreeform = true)
            } else {
              panelBindings?.feedbackLine?.text =
                if (isIndo) "${app.defaultLabel} belum terpasang" else "${app.defaultLabel} not installed"
            }
          }
        }
      },
      onLaunchGame = { game ->
        triggerHaptic(18L)
        launchedGamePkg = game.packageName
        activeGameLaunchedAtMs = System.currentTimeMillis()
        monitorSinceMs = activeGameLaunchedAtMs
        collapseControlCenter()
        tweaksManager.launchApp(game.packageName)
      },
      onScreenshot = {
        launchCaptureConsentFromOverlay(ScreenRecordConsentActivity.MODE_SCREENSHOT, countdownSec = 0)
      },
      onScreenRecorder = {
        if (ScreenRecorderStateHolder.state.value.isRecording || ScreenRecorderStateHolder.state.value.countdownRemainingSec > 0) {
          ScreenRecorderService.stopRecording(this)
          panelBindings?.recTileBtn?.text = "Screen Rec"
          panelBindings?.feedbackLine?.text =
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
          panelBindings?.voiceTileBtn?.text = "Voice: ${activeVoicePreset.name.take(5)}"
          panelBindings?.feedbackLine?.text = "Voice FX: ${activeVoicePreset.name}"
        }
      },
      onBoostMemory = {
        triggerHaptic(22L)
        panelBindings?.feedbackLine?.text = if (isIndo) "Mengoptimalkan DRX..." else "Optimizing DRX..."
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
          panelBindings?.feedbackLine?.text =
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
              x = currentPrefs.hudPosX,
              y = currentPrefs.hudPosY,
              alpha = currentPrefs.hudOpacity,
              autoHide = currentPrefs.hudAutoHide,
              monitoringActive = currentPrefs.deviceMonitoringActive,
            )
            miniWindowManager.setHudOverlayVisible(isHudVisible)
          } else {
            miniWindowManager.dismissLiveHud(notifyCallback = false)
          }
          panelBindings?.hudToggleBtn?.text = if (next) "HUD ON" else "HUD"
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
        panelBindings?.feedbackLine?.text =
          if (isIndo) "Mengukur ping TCP 1.1.1.1..." else "Probing TCP ping 1.1.1.1..."
        serviceScope.launch {
          val rttMs = NetworkDiagnosticsManager().measureSinglePing("1.1.1.1")
          withContext(Dispatchers.Main) {
            panelBindings?.feedbackLine?.text =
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
        panelBindings?.mainCard?.alpha = clamped
        panelBindings?.dockContainer?.alpha = clamped
        panelBindings?.opacityReadoutText?.text =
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
          removeEdgeHandle()
          attachEdgeHandle()
          rebuildControlCenterInPlace()
        }
      },
      onToggleAutoHide = { enabled ->
        currentPrefs = currentPrefs.copy(floatingAutoHide = enabled)
        panelBindings?.autoHideToggleBtn?.text =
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
        performExplicitStop("Closed from Floating HUD")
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
    )
  }

  private fun styleProfileSelection(active: GamingProfile) {
    val b = panelBindings ?: return
    val isBal = active != GamingProfile.PERFORMANCE
    b.balancedBtn.background =
      GradientDrawable().apply {
        setColor((if (isBal) "#1677FF" else "#172232").toColorInt())
        setStroke(1, (if (isBal) "#22D3EE" else "#27364A").toColorInt())
        cornerRadius = dp(12).toFloat()
      }
    b.performanceBtn.background =
      GradientDrawable().apply {
        setColor((if (!isBal) "#1677FF" else "#172232").toColorInt())
        setStroke(1, (if (!isBal) "#22D3EE" else "#27364A").toColorInt())
        cornerRadius = dp(12).toFloat()
      }
  }

  private fun refreshGamesTabList() {
    val b = panelBindings ?: return
    val isIndo = currentPrefs.language.code == "id"
    serviceScope.launch {
      val games = withContext(Dispatchers.IO) { runCatching { repository.allGames.first() }.getOrDefault(cachedGames) }
      cachedGames = games
      if (isExpanded && panelBindings === b) {
        DrxControlIsland2Builder.populateGamesTab(
          context = this@FloatingSidebarService,
          bindings = b,
          games = games,
          tweaksManager = tweaksManager,
          isIndo = isIndo,
          activeGamePkg = launchedGamePkg ?: lastForegroundPkg,
          onLaunchGame = { game ->
            launchedGamePkg = game.packageName
            activeGameLaunchedAtMs = System.currentTimeMillis()
            monitorSinceMs = activeGameLaunchedAtMs
            collapseControlCenter()
            tweaksManager.launchApp(game.packageName)
          },
          onOpenLibrary = { openAppRoute(MainRoutes.TOOLS) },
        )
      }
    }
  }

  private fun collapseControlCenter(
    immediate: Boolean = false,
    keepHandleHidden: Boolean = false,
  ) {
    val shouldShowHandle = !keepHandleHidden && isRunning && isHudVisible && !suppressHandleVisibilityForScreenshot
    if (!isExpanded) {
      if (immediate) {
        panelBackdrop?.let {
          it.animate().cancel()
          safeRemoveView(it)
        }
        panelBindings?.rootAssembly?.animate()?.cancel()
        panelBackdrop = null
        panelBindings = null
      }
      if (shouldShowHandle) {
        handleView?.visibility = View.VISIBLE
        scheduleAutoHide()
      } else if (keepHandleHidden) {
        handleView?.visibility = View.GONE
      }
      return
    }
    isExpanded = false
    panelBindings?.fpsGauge?.stopPulse()
    val backdrop = panelBackdrop
    val root = panelBindings?.rootAssembly
    val isRight = currentPrefs.floatingEdgeSide == 1
    val slideOut = if (isRight) dp(64).toFloat() else -dp(64).toFloat()

    if (backdrop != null && root != null && currentPrefs.animationsEnabled && !immediate) {
      backdrop.animate().alpha(0f).setDuration(140L).start()
      root.animate()
        .translationX(slideOut)
        .alpha(0f)
        .setDuration(140L)
        .setInterpolator(DecelerateInterpolator())
        .withEndAction {
          safeRemoveView(backdrop)
          panelBackdrop = null
          panelBindings = null
          if (!keepHandleHidden && isRunning && isHudVisible && !suppressHandleVisibilityForScreenshot) {
            handleView?.visibility = View.VISIBLE
            scheduleAutoHide()
          }
        }
        .start()
    } else {
      backdrop?.animate()?.cancel()
      root?.animate()?.cancel()
      backdrop?.let { safeRemoveView(it) }
      panelBackdrop = null
      panelBindings = null
      if (shouldShowHandle) {
        handleView?.visibility = View.VISIBLE
        scheduleAutoHide()
      } else if (keepHandleHidden) {
        handleView?.visibility = View.GONE
      }
    }
  }

  private fun openAppRoute(route: String) {
    collapseControlCenter()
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
      x = currentPrefs.miniWindowX,
      y = currentPrefs.miniWindowY,
      wDp = currentPrefs.miniWindowW,
      hDp = currentPrefs.miniWindowH,
      alpha = currentPrefs.miniWindowAlpha,
    )
  }

  private fun updateLiveMetrics() {
    val b = panelBindings ?: return
    val snap = telemetryMonitor.readSnapshot()
    val rec = ScreenRecorderStateHolder.state.value
    DrxControlIsland2Builder.bindLiveTelemetry(
      bindings = b,
      telemetry = snap,
      prefs = currentPrefs,
      elapsedSeconds = elapsedSeconds,
      timerRunning = timerRunning,
      isRecording = rec.isRecording,
      recElapsedSeconds = rec.elapsedSeconds,
      isIndo = currentPrefs.language.code == "id",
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
    suppressAutoCloseUntilElapsedMs = SystemClock.elapsedRealtime() + 15_000L
    val intent =
      Intent(this, ScreenRecordConsentActivity::class.java)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_MULTIPLE_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
        .putExtra(ScreenRecordConsentActivity.EXTRA_CAPTURE_MODE, mode)
        .putExtra(ScreenRecordConsentActivity.EXTRA_COUNTDOWN_SEC, countdownSec)

    if (mode == ScreenRecordConsentActivity.MODE_SCREENSHOT) {
      suppressHandleVisibilityForScreenshot = true
      handler.removeCallbacks(autoHideRunnable)
      restoreHandleRunnable?.let { handler.removeCallbacks(it) }
      screenshotRestoreJob?.cancel()
      handleView?.animate()?.cancel()
      handleView?.visibility = View.INVISIBLE
      collapseControlCenter(immediate = true, keepHandleHidden = true)
      ScreenRecorderStateHolder.clearMessages()

      val baselineUri = ScreenRecorderStateHolder.state.value.lastCapturedScreenshot?.uriString
      val baselineStatus = ScreenRecorderStateHolder.state.value.statusMessage
      val baselineErr = ScreenRecorderStateHolder.state.value.errorMessage

      fun restoreHandleNow() {
        restoreHandleRunnable?.let { handler.removeCallbacks(it) }
        screenshotRestoreJob?.cancel()
        suppressHandleVisibilityForScreenshot = false
        if (isRunning && isHudVisible && !isExpanded) {
          handleView?.visibility = View.VISIBLE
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
      val nm = getSystemService(NotificationManager::class.java)
      val channel =
        NotificationChannel(
          CHANNEL_ID,
          getString(R.string.floating_service_channel_name),
          NotificationManager.IMPORTANCE_LOW,
        ).apply {
          description = getString(R.string.floating_service_channel_desc)
          setShowBadge(false)
        }
      nm.createNotificationChannel(channel)
    }
  }

  private fun startForegroundNotification() {
    val openIntent =
      PendingIntent.getActivity(
        this,
        0,
        Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
      )
    val stopIntent =
      PendingIntent.getService(
        this,
        1,
        Intent(this, FloatingSidebarService::class.java).setAction(ACTION_STOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
      )

    val notification: Notification =
      NotificationCompat.Builder(this, CHANNEL_ID)
        .setSmallIcon(R.mipmap.ic_launcher)
        .setContentTitle("DRX GAME TURBO PRO")
        .setContentText("Floating Gaming HUD is active.")
        .setOngoing(true)
        .setContentIntent(openIntent)
        .addAction(0, "Open DRX", openIntent)
        .addAction(0, "Stop Floating HUD", stopIntent)
        .build()

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
      ServiceCompat.startForeground(this, NOTIF_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
    } else {
      startForeground(NOTIF_ID, notification)
    }
  }

  private fun overlayWindowType(): Int =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
    } else {
      @Suppress("DEPRECATION") WindowManager.LayoutParams.TYPE_PHONE
    }

  private fun safeAddView(view: View, params: WindowManager.LayoutParams): Boolean =
    try {
      if (!Settings.canDrawOverlays(this)) false
      else {
        windowManager.addView(view, params)
        true
      }
    } catch (_: Throwable) {
      false
    }

  private fun safeUpdateViewLayout(view: View, params: WindowManager.LayoutParams) {
    try {
      if (view.isAttachedToWindow) windowManager.updateViewLayout(view, params)
    } catch (_: Throwable) {
    }
  }

  private fun safeRemoveView(view: View) {
    try {
      if (view.isAttachedToWindow) windowManager.removeView(view)
    } catch (_: Throwable) {
    }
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
    handler.removeCallbacks(ticker)
    handler.removeCallbacks(autoHideRunnable)
    restoreHandleRunnable?.let { handler.removeCallbacks(it) }
    screenshotRestoreJob?.cancel()
    panelBindings?.fpsGauge?.stopPulse()
    voiceEngine.stopAll()
    telemetryMonitor.stopFpsMonitoring()
    miniWindowManager.dismissAll()
    panelBackdrop?.let { safeRemoveView(it) }
    panelBackdrop = null
    panelBindings = null
    removeEdgeHandle()
    if (explicitStopRequested) {
      FloatingOverlayStatusTracker.updateStatus(FloatingOverlayStatus.STOPPED, "Service destroyed")
    } else {
      FloatingOverlayStatusTracker.logEvent("Service destroyed by OS")
    }
    serviceScope.cancel()
    super.onDestroy()
  }

  override fun onBind(intent: Intent?): IBinder? = null
}
