package com.example.system

import android.annotation.SuppressLint
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.data.db.DrxDatabase
import com.example.data.db.DrxRepository
import com.example.data.model.AdaptiveDeviceMode
import com.example.data.model.LanguageMode
import com.example.data.model.PetAnimationState
import com.example.data.model.PetLivingBehaviorState
import com.example.data.model.StreakPetCatalog
import com.example.data.model.StreakPetStateSnapshot
import com.example.data.prefs.DrxPreferences
import com.example.data.prefs.DrxUserPrefs
import kotlin.math.abs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/**
 * Independent overlay service for the DRX Streak Pet virtual companion.
 * Completely decoupled from FloatingSidebarService so closing either overlay never stops the other.
 */
class FloatingStreakPetService : Service() {

  companion object {
    const val ACTION_SHOW_PET = "com.example.drx.STREAK_PET_SHOW"
    const val ACTION_HIDE_PET = "com.example.drx.STREAK_PET_HIDE"
    const val ACTION_STOP_PET = "com.example.drx.STREAK_PET_STOP"
    const val ACTION_REACT_REWARD = "com.example.drx.STREAK_PET_REACT"
    const val EXTRA_SPEECH_TEXT = "extra_speech_text"

    @Volatile var isRunning: Boolean = false
      private set

    fun notifyRewardReaction(context: Context, speechText: String) {
      if (!isRunning || !StreakPetLifecycleCoordinator.state.value.shouldShowOverlayView) return
      val appCtx = context.applicationContext ?: return
      val intent =
        Intent(appCtx, FloatingStreakPetService::class.java).apply {
          action = ACTION_REACT_REWARD
          putExtra(EXTRA_SPEECH_TEXT, speechText)
        }
      runCatching { appCtx.startService(intent) }
    }
  }

  private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
  private val handler = Handler(Looper.getMainLooper())

  private lateinit var windowManager: WindowManager
  private lateinit var prefs: DrxPreferences
  private lateinit var repository: DrxRepository

  private var rootContainer: LinearLayout? = null
  private var bubbleTextView: TextView? = null
  private var miniPanelCard: LinearLayout? = null
  private var panelTitleText: TextView? = null
  private var panelStatusText: TextView? = null
  private var panelStatsText: TextView? = null
  private var petView: StreakPetOverlayView? = null
  private var layoutParams: WindowManager.LayoutParams? = null
  private var isViewAttached = false

  private var latestPrefs: DrxUserPrefs = DrxUserPrefs()
  private var latestProfile: com.example.data.db.StreakPetProfileEntity? = null
  private var latestSnapshot: StreakPetStateSnapshot = StreakPetStateSnapshot()
  private var transientAnimOverride: PetAnimationState? = null
  private var transientAnimUntilMs: Long = 0L
  private var isMenuExpanded = false

  private val hideBubbleRunnable = Runnable {
    bubbleTextView?.visibility = View.GONE
  }

  private val resetAnimRunnable = Runnable {
    transientAnimOverride = null
    transientAnimUntilMs = 0L
    renderPetState()
  }

  private val screenReceiver =
    object : BroadcastReceiver() {
      override fun onReceive(context: Context?, intent: Intent?) {
        when (intent?.action) {
          Intent.ACTION_SCREEN_OFF -> {
            StreakPetLifecycleCoordinator.onScreenStateChanged(this@FloatingStreakPetService, false)
            StreakPetPlaySessionTracker.onScreenStateChanged(false)
          }
          Intent.ACTION_SCREEN_ON -> {
            StreakPetLifecycleCoordinator.onScreenStateChanged(this@FloatingStreakPetService, true)
            StreakPetPlaySessionTracker.onScreenStateChanged(true)
          }
        }
      }
    }

  override fun onCreate() {
    super.onCreate()
    isRunning = true
    StreakPetLifecycleCoordinator.markServiceRunning(true)
    windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
    prefs = DrxPreferences(applicationContext)
    repository = DrxRepository(DrxDatabase.getInstance(applicationContext))

    val filter =
      IntentFilter().apply {
        addAction(Intent.ACTION_SCREEN_OFF)
        addAction(Intent.ACTION_SCREEN_ON)
      }
    ContextCompat.registerReceiver(this, screenReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)

    observeState()
  }

  override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
    when (intent?.action) {
      ACTION_STOP_PET -> {
        removeOverlayWindow()
        stopSelf()
        return START_NOT_STICKY
      }
      ACTION_HIDE_PET -> {
        setOverlayVisible(false)
      }
      ACTION_REACT_REWARD -> {
        val speech = intent.getStringExtra(EXTRA_SPEECH_TEXT).orEmpty()
        if (StreakPetLifecycleCoordinator.state.value.shouldShowOverlayView) {
          ensureOverlayAttached()
          setOverlayVisible(true)
          triggerAnimation(PetAnimationState.HAPPY, durationMs = 2600L)
          if (speech.isNotBlank()) showSpeechBubble(speech)
        }
      }
      ACTION_SHOW_PET, null -> {
        if (!Settings.canDrawOverlays(this)) {
          removeOverlayWindow()
          stopSelf()
          return START_NOT_STICKY
        }
        val coordinatorState = StreakPetLifecycleCoordinator.state.value
        if (coordinatorState.shouldShowOverlayView) {
          ensureOverlayAttached()
          setOverlayVisible(true)
        } else {
          setOverlayVisible(false)
        }
      }
    }
    return START_NOT_STICKY
  }

  override fun onTaskRemoved(rootIntent: Intent?) {
    super.onTaskRemoved(rootIntent)
    StreakPetLifecycleCoordinator.onHostAppDestroyed(this)
    removeOverlayWindow()
    stopSelf()
  }

  override fun onDestroy() {
    isRunning = false
    StreakPetLifecycleCoordinator.markServiceRunning(false)
    handler.removeCallbacksAndMessages(null)
    runCatching { unregisterReceiver(screenReceiver) }
    removeOverlayWindow()
    serviceScope.cancel()
    super.onDestroy()
  }

  override fun onBind(intent: Intent?): IBinder? = null

  private fun observeState() {
    serviceScope.launch {
      combine(
        prefs.prefsFlow,
        repository.streakPetProfile,
        repository.streakPetLoadouts,
        StreakPetLifecycleCoordinator.state,
      ) { userPrefs, profile, loadouts, lifecycle ->
        QuadData(userPrefs, profile, loadouts, lifecycle)
      }.collect { (userPrefs, profile, loadouts, lifecycle) ->
        latestPrefs = userPrefs
        latestProfile = profile
        latestSnapshot =
          StreakPetEngine.buildStateSnapshot(
            profile = profile,
            wardrobe = emptyList(),
            loadouts = loadouts,
            dailyMinMinutes = userPrefs.streakPetDailyMinMinutes,
          )

        if (!userPrefs.streakPetEnabled || !Settings.canDrawOverlays(this@FloatingStreakPetService)) {
          removeOverlayWindow()
          stopSelf()
          return@collect
        }

        if (lifecycle.shouldShowOverlayView) {
          ensureOverlayAttached()
          updateSizeAlphaAndPositionFromPrefs(userPrefs)
          updateMiniPanelContent()
          setOverlayVisible(true)
          renderPetState()
        } else {
          setOverlayVisible(false)
        }
      }
    }

    serviceScope.launch {
      StreakPetPlaySessionTracker.latestRewardEvent.collect { reward ->
        if (reward != null && StreakPetLifecycleCoordinator.state.value.shouldShowOverlayView) {
          val anim = if (reward.leveledUp) PetAnimationState.LEVEL_UP else PetAnimationState.HAPPY
          triggerAnimation(anim, durationMs = 2800L)
          if (reward.speechBubbleText.isNotBlank()) {
            showSpeechBubble(reward.speechBubbleText)
          }
          StreakPetPlaySessionTracker.clearRewardEvent()
        }
      }
    }
  }

  @SuppressLint("ClickableViewAccessibility")
  private fun ensureOverlayAttached() {
    if (isViewAttached || !Settings.canDrawOverlays(this)) return

    val dm = resources.displayMetrics
    val container =
      LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER_HORIZONTAL
        alpha = latestPrefs.streakPetAlpha.coerceIn(0.35f, 1.0f)
      }

    val bubble =
      TextView(this).apply {
        visibility = View.GONE
        setTextColor(Color.WHITE)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
        setPadding(dp(10), dp(6), dp(10), dp(6))
        maxWidth = dp(185)
        background =
          GradientDrawable().apply {
            setColor(0xEB0A1628.toInt())
            cornerRadius = dp(12).toFloat()
            setStroke(dp(1), 0xFF12D9FF.toInt())
          }
      }

    val panel =
      LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        visibility = View.GONE
        setPadding(dp(12), dp(10), dp(12), dp(8))
        background =
          GradientDrawable().apply {
            setColor(0xED091322.toInt())
            cornerRadius = dp(16).toFloat()
            setStroke(dp(1), 0xFF00E5FF.toInt())
          }
      }

    val headerRow =
      LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
      }
    val titleTv =
      TextView(this).apply {
        setTextColor(Color.WHITE)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
        setTypeface(typeface, Typeface.BOLD)
        layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
      }
    val statusTv =
      TextView(this).apply {
        setTextColor(0xFF00E5FF.toInt())
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
        setTypeface(typeface, Typeface.BOLD)
        setPadding(dp(8), dp(2), 0, dp(2))
      }
    headerRow.addView(titleTv)
    headerRow.addView(statusTv)

    val statsTv =
      TextView(this).apply {
        setTextColor(0xFFBBD2E8.toInt())
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
        setPadding(0, dp(3), 0, dp(6))
      }

    val isIndo = latestPrefs.language == LanguageMode.INDONESIAN
    val actionRow =
      LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
      }
    actionRow.addView(
      createMiniPillButton(if (isIndo) "Buka Pet" else "Open Pet") {
        isMenuExpanded = false
        panel.visibility = View.GONE
        openStreakPetPage(null)
      }
    )
    actionRow.addView(
      createMiniPillButton("Wardrobe") {
        isMenuExpanded = false
        panel.visibility = View.GONE
        openStreakPetPage("wardrobe")
      }
    )
    actionRow.addView(
      createMiniPillButton(if (isIndo) "Sembunyi" else "Hide") {
        isMenuExpanded = false
        panel.visibility = View.GONE
        StreakPetLifecycleCoordinator.setUserTemporarilyHidden(this, true)
      }
    )
    actionRow.addView(
      createMiniPillButton("X") {
        serviceScope.launch {
          prefs.setStreakPetEnabled(false)
        }
        removeOverlayWindow()
        stopSelf()
      }
    )

    panel.addView(headerRow)
    panel.addView(statsTv)
    panel.addView(actionRow)

    val sizePx = computePetPixelSize(latestPrefs.streakPetSizeScale)
    val petCanvas =
      StreakPetOverlayView(this).apply {
        layoutParams = FrameLayout.LayoutParams(sizePx, sizePx)
      }

    val petFrame =
      FrameLayout(this).apply {
        addView(petCanvas)
      }

    container.addView(bubble)
    container.addView(panel)
    container.addView(petFrame)

    val safeBottom = dp(112)
    val safeTop = dp(56)
    val defaultX =
      if (latestPrefs.streakPetPosX >= 0) latestPrefs.streakPetPosX
      else (dm.widthPixels - sizePx - dp(16)).coerceAtLeast(dp(12))
    val defaultY =
      if (latestPrefs.streakPetPosY >= 0) latestPrefs.streakPetPosY
      else (dm.heightPixels - sizePx - safeBottom).coerceAtLeast(safeTop)

    val params =
      WindowManager.LayoutParams(
        WindowManager.LayoutParams.WRAP_CONTENT,
        WindowManager.LayoutParams.WRAP_CONTENT,
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        else @Suppress("DEPRECATION") WindowManager.LayoutParams.TYPE_PHONE,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
          WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
        PixelFormat.TRANSLUCENT,
      ).apply {
        gravity = Gravity.TOP or Gravity.START
        x = defaultX
        y = defaultY
      }

    val touchSlop = ViewConfiguration.get(this).scaledTouchSlop
    var downRawX = 0f
    var downRawY = 0f
    var startParamX = 0
    var startParamY = 0
    var dragging = false
    var lastTapMs = 0L

    val longPressRunnable = Runnable {
      if (!dragging) {
        openStreakPetPage("wardrobe")
      }
    }

    petFrame.setOnTouchListener { _, event ->
      when (event.actionMasked) {
        MotionEvent.ACTION_DOWN -> {
          downRawX = event.rawX
          downRawY = event.rawY
          startParamX = params.x
          startParamY = params.y
          dragging = false
          handler.postDelayed(longPressRunnable, 550L)
          true
        }
        MotionEvent.ACTION_MOVE -> {
          val dx = event.rawX - downRawX
          val dy = event.rawY - downRawY
          if (!dragging && (abs(dx) > touchSlop || abs(dy) > touchSlop)) {
            dragging = true
            handler.removeCallbacks(longPressRunnable)
          }
          if (dragging && isViewAttached) {
            val safeMarginX = dp(8)
            val safeBottomInset = dp(96)
            val maxX = (dm.widthPixels - container.width.coerceAtLeast(sizePx) - safeMarginX).coerceAtLeast(safeMarginX)
            val maxY = (dm.heightPixels - container.height.coerceAtLeast(sizePx) - safeBottomInset).coerceAtLeast(safeTop)
            params.x = (startParamX + dx.toInt()).coerceIn(safeMarginX, maxX)
            params.y = (startParamY + dy.toInt()).coerceIn(safeTop, maxY)
            runCatching { windowManager.updateViewLayout(container, params) }
          }
          true
        }
        MotionEvent.ACTION_UP -> {
          handler.removeCallbacks(longPressRunnable)
          if (dragging) {
            serviceScope.launch {
              prefs.setStreakPetPosition(params.x, params.y)
            }
          } else {
            val now = System.currentTimeMillis()
            val isSleeping = latestSnapshot.behaviorState == PetLivingBehaviorState.SLEEPING
            if (now - lastTapMs <= 300L && !isSleeping) {
              lastTapMs = 0L
              triggerAnimation(PetAnimationState.SPECIAL, durationMs = 2200L)
              val msg =
                if (latestPrefs.language == LanguageMode.INDONESIAN) {
                  "${latestSnapshot.resolvedCharacterName()} siap nge-boost!"
                } else {
                  "${latestSnapshot.resolvedCharacterName()} ready to boost!"
                }
              showSpeechBubble(msg)
            } else {
              lastTapMs = now
              isMenuExpanded = !isMenuExpanded
              panel.visibility = if (isMenuExpanded) View.VISIBLE else View.GONE
              updateMiniPanelContent()
              if (!isSleeping) {
                triggerAnimation(PetAnimationState.HAPPY, durationMs = 1400L)
              }
              val speech =
                StreakPetEngine.resolveSpeechBubble(
                  profile = latestProfile,
                  isIndo = latestPrefs.language == LanguageMode.INDONESIAN,
                  behaviorState = latestSnapshot.behaviorState,
                )
              showSpeechBubble(speech)
            }
          }
          true
        }
        MotionEvent.ACTION_CANCEL -> {
          handler.removeCallbacks(longPressRunnable)
          true
        }
        else -> false
      }
    }

    runCatching {
      windowManager.addView(container, params)
      rootContainer = container
      bubbleTextView = bubble
      miniPanelCard = panel
      panelTitleText = titleTv
      panelStatusText = statusTv
      panelStatsText = statsTv
      petView = petCanvas
      layoutParams = params
      isViewAttached = true
      updateMiniPanelContent()
      renderPetState()
    }
  }

  private fun updateMiniPanelContent() {
    val snap = latestSnapshot
    val isIndo = latestPrefs.language == LanguageMode.INDONESIAN
    panelTitleText?.text = "${snap.resolvedCharacterName()} • Lv.${snap.level}"
    val statusText = if (isIndo) snap.statusIndicator.labelId else snap.statusIndicator.labelEn
    panelStatusText?.text = statusText.uppercase()
    panelStatusText?.setTextColor((snap.statusIndicator.colorHex or 0xFF000000L).toInt())
    val xpText =
      if (snap.level >= StreakPetCatalog.MAX_LEVEL) "MAX"
      else "${snap.xpIntoCurrentLevel}/${snap.xpRequiredForNextLevel}"
    panelStatsText?.text =
      if (isIndo) "${snap.rank.labelId} • Streak ${snap.currentDailyStreak}h • EXP $xpText"
      else "${snap.rank.labelEn} • ${snap.currentDailyStreak}d Streak • EXP $xpText"
  }

  private fun createMiniPillButton(label: String, onClick: () -> Unit): TextView {
    return TextView(this).apply {
      text = label
      gravity = Gravity.CENTER
      minHeight = dp(38)
      setTextColor(0xFF7CF7FF.toInt())
      setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
      setPadding(dp(8), dp(6), dp(8), dp(6))
      setOnClickListener { onClick() }
    }
  }

  private fun openStreakPetPage(section: String? = null) {
    val route =
      if (section.isNullOrBlank()) "drx://streak_pet"
      else "drx://streak_pet?section=$section"
    val intent =
      Intent(this, MainActivity::class.java).apply {
        putExtra("open_route", route)
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
      }
    runCatching { startActivity(intent) }
  }

  private fun showSpeechBubble(text: String) {
    if (!latestPrefs.streakPetSpeechBubblesEnabled) return
    val tv = bubbleTextView ?: return
    handler.removeCallbacks(hideBubbleRunnable)
    tv.text = text
    tv.visibility = View.VISIBLE
    handler.postDelayed(hideBubbleRunnable, 3_200L)
  }

  private fun triggerAnimation(state: PetAnimationState, durationMs: Long) {
    transientAnimOverride = state
    transientAnimUntilMs = System.currentTimeMillis() + durationMs
    handler.removeCallbacks(resetAnimRunnable)
    renderPetState()
    handler.postDelayed(resetAnimRunnable, durationMs)
  }

  private fun renderPetState() {
    val view = petView ?: return
    val snap = latestSnapshot
    val activeAnim =
      if (transientAnimOverride != null && System.currentTimeMillis() < transientAnimUntilMs) {
        transientAnimOverride!!
      } else {
        snap.behaviorState.toAnimationState()
      }
    val spec =
      StreakPetVisualSpec.resolve(
        character = snap.activeCharacter,
        loadout = snap.activeLoadout,
        mood = snap.mood,
        animationState = activeAnim,
        customPortraitPath = snap.customPortraitPaths[snap.activeCharacter],
        behaviorState = snap.behaviorState,
      )
    val lowEnd = latestPrefs.adaptiveDeviceMode == AdaptiveDeviceMode.LOW_END
    view.updateVisualState(
      spec = spec,
      animationsEnabled = latestPrefs.streakPetAnimationsEnabled && latestPrefs.animationsEnabled,
      lowEndThrottle = lowEnd,
    )
  }

  private fun updateSizeAlphaAndPositionFromPrefs(userPrefs: DrxUserPrefs) {
    val view = petView ?: return
    val container = rootContainer ?: return
    val params = layoutParams ?: return
    val targetAlpha = userPrefs.streakPetAlpha.coerceIn(0.35f, 1.0f)
    if (container.alpha != targetAlpha) {
      container.alpha = targetAlpha
    }
    val targetSize = computePetPixelSize(userPrefs.streakPetSizeScale)
    if (view.layoutParams.width != targetSize) {
      view.layoutParams = FrameLayout.LayoutParams(targetSize, targetSize)
      view.requestLayout()
    }
    if (userPrefs.streakPetPosX >= 0 && userPrefs.streakPetPosY >= 0 && isViewAttached) {
      if (params.x != userPrefs.streakPetPosX || params.y != userPrefs.streakPetPosY) {
        params.x = userPrefs.streakPetPosX
        params.y = userPrefs.streakPetPosY
        runCatching { windowManager.updateViewLayout(container, params) }
      }
    }
  }

  private fun setOverlayVisible(visible: Boolean) {
    val container = rootContainer ?: return
    val targetVis = if (visible) View.VISIBLE else View.GONE
    if (container.visibility != targetVis) {
      container.visibility = targetVis
    }
    if (!visible) {
      isMenuExpanded = false
      miniPanelCard?.visibility = View.GONE
      bubbleTextView?.visibility = View.GONE
    }
  }

  private fun removeOverlayWindow() {
    val container = rootContainer
    if (container != null && isViewAttached) {
      runCatching { windowManager.removeViewImmediate(container) }
    }
    isViewAttached = false
    rootContainer = null
    bubbleTextView = null
    miniPanelCard = null
    panelTitleText = null
    panelStatusText = null
    panelStatsText = null
    petView = null
    layoutParams = null
  }

  private fun computePetPixelSize(scale: Float): Int {
    val baseDp = (92f * scale.coerceIn(0.65f, 1.45f)).toInt()
    return dp(baseDp)
  }

  private fun dp(value: Int): Int =
    TypedValue.applyDimension(
      TypedValue.COMPLEX_UNIT_DIP,
      value.toFloat(),
      resources.displayMetrics,
    ).toInt()

  private data class QuadData(
    val prefs: DrxUserPrefs,
    val profile: com.example.data.db.StreakPetProfileEntity?,
    val loadouts: List<com.example.data.db.StreakPetLoadoutEntity>,
    val lifecycle: StreakPetOverlayState,
  )
}
