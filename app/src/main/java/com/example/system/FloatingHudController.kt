package com.example.system

import android.content.Context
import android.graphics.PixelFormat
import android.os.Build
import android.os.SystemClock
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator
import android.widget.FrameLayout
import com.example.data.model.FloatingTriggerStyle
import com.example.data.prefs.DrxUserPrefs

enum class OverlayLifecycleState {
  DESTROYED,
  CREATED_HIDDEN,
  SHOWING,
}

class FloatingHudController(
  private val context: Context,
  private val windowManager: WindowManager,
  private val canDrawOverlaysProvider: () -> Boolean = { Settings.canDrawOverlays(context) },
) {
  companion object {
    const val MAX_RECOVERY_ATTEMPTS = 3
    private val RECOVERY_BACKOFF_MS = longArrayOf(1_000L, 2_500L, 5_000L)
  }

  var overlayState: OverlayLifecycleState = OverlayLifecycleState.DESTROYED
    private set

  var handleView: View? = null
    private set

  var handleLayoutParams: WindowManager.LayoutParams? = null
    private set

  var panelBackdrop: FrameLayout? = null
    private set

  var panelBindings: ControlIsland2Bindings? = null
    private set

  var isExpanded: Boolean = false
    private set

  var suppressHandleForScreenshot: Boolean = false

  var recoveryAttempts: Int = 0
    private set

  private var lastRecoveryAttemptElapsedMs: Long = 0L
  private var lastShownReason: String? = null
  private var lastHiddenReason: String? = null
  private var currentEdgeSide: Int = -1
  private var currentTriggerStyle: FloatingTriggerStyle? = null
  private var handleUnexpectedlyDetached: Boolean = false
  private var isRemovingHandleIntentionally: Boolean = false

  fun isHandleHealthy(): Boolean = handleView != null && !handleUnexpectedlyDetached

  fun createOverlay(
    prefs: DrxUserPrefs,
    buildHandleView: (WindowManager.LayoutParams) -> View,
  ): Boolean {
    if (!canDrawOverlaysProvider()) {
      FloatingOverlayStatusTracker.logDiagnostic(
        category = FloatingDiagnosticCategory.PERMISSION,
        summary = "createOverlay skipped — overlay permission missing",
        overlayState = overlayState.name,
      )
      return false
    }

    val existing = handleView
    if (existing != null &&
      !handleUnexpectedlyDetached &&
      currentEdgeSide == prefs.floatingEdgeSide &&
      currentTriggerStyle == prefs.floatingTriggerStyle
    ) {
      if (overlayState == OverlayLifecycleState.DESTROYED) {
        overlayState =
          if (existing.visibility == View.VISIBLE) OverlayLifecycleState.SHOWING
          else OverlayLifecycleState.CREATED_HIDDEN
      }
      return true
    }

    if (existing != null) {
      isRemovingHandleIntentionally = true
      removeViewSafely(existing, "recreate_edge_handle")
      isRemovingHandleIntentionally = false
      handleView = null
      handleLayoutParams = null
    }

    val isRight = prefs.floatingEdgeSide == 1
    val params =
      WindowManager.LayoutParams(
        WindowManager.LayoutParams.WRAP_CONTENT,
        WindowManager.LayoutParams.WRAP_CONTENT,
        overlayWindowType(),
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
        PixelFormat.TRANSLUCENT,
      ).apply {
        gravity = Gravity.TOP or (if (isRight) Gravity.END else Gravity.START)
        x = 0
        y = clampY(prefs.floatingPosY)
      }

    handleUnexpectedlyDetached = false
    val newHandle = buildHandleView(params).apply {
      visibility = View.GONE
      alpha = prefs.floatingHandleAlpha.sanitizeFinite(0.85f).coerceIn(0.20f, 1f)
      addOnAttachStateChangeListener(
        object : View.OnAttachStateChangeListener {
          override fun onViewAttachedToWindow(v: View) {
            if (handleView === v) {
              handleUnexpectedlyDetached = false
            }
          }

          override fun onViewDetachedFromWindow(v: View) {
            if (handleView === v && !isRemovingHandleIntentionally && overlayState != OverlayLifecycleState.DESTROYED) {
              handleUnexpectedlyDetached = true
            }
          }
        }
      )
    }

    if (!addViewSafely(newHandle, params, "create_handle")) {
      return false
    }

    handleView = newHandle
    handleLayoutParams = params
    currentEdgeSide = prefs.floatingEdgeSide
    currentTriggerStyle = prefs.floatingTriggerStyle
    overlayState = OverlayLifecycleState.CREATED_HIDDEN
    recoveryAttempts = 0
    FloatingOverlayStatusTracker.logDiagnostic(
      category = FloatingDiagnosticCategory.OVERLAY_VISIBILITY,
      summary = "Overlay handle created (hidden)",
      detail = "side=${if (isRight) "RIGHT" else "LEFT"} style=${prefs.floatingTriggerStyle.id} y=${params.y}",
      overlayState = overlayState.name,
    )
    return true
  }

  fun showOverlay(
    reason: String,
    prefs: DrxUserPrefs,
    buildHandleView: (WindowManager.LayoutParams) -> View,
  ): Boolean {
    if (!canDrawOverlaysProvider()) return false

    if (handleView == null ||
      handleUnexpectedlyDetached ||
      currentEdgeSide != prefs.floatingEdgeSide ||
      currentTriggerStyle != prefs.floatingTriggerStyle
    ) {
      if (!createOverlay(prefs, buildHandleView)) {
        return false
      }
    }

    val wasAlreadyShowing = overlayState == OverlayLifecycleState.SHOWING
    overlayState = OverlayLifecycleState.SHOWING
    recoveryAttempts = 0

    if (!isExpanded && !suppressHandleForScreenshot) {
      handleView?.let { v ->
        if (v.visibility != View.VISIBLE) {
          v.visibility = View.VISIBLE
        }
        v.alpha = prefs.floatingHandleAlpha.sanitizeFinite(0.85f).coerceIn(0.20f, 1f)
      }
    }
    if (isExpanded) {
      panelBackdrop?.visibility = View.VISIBLE
    }

    if (!wasAlreadyShowing || lastShownReason != reason) {
      lastShownReason = reason
      lastHiddenReason = null
      FloatingOverlayStatusTracker.updateStatus(
        status = FloatingOverlayStatus.RUNNING,
        message = "Overlay shown ($reason)",
        category = FloatingDiagnosticCategory.OVERLAY_VISIBILITY,
        overlayState = overlayState.name,
      )
    }
    return true
  }

  fun hideOverlay(reason: String) {
    val wasShowing = overlayState == OverlayLifecycleState.SHOWING || isExpanded || handleView?.visibility == View.VISIBLE
    if (isExpanded) {
      collapsePanel(immediate = true, keepHandleHidden = true)
    }
    handleView?.let { v ->
      v.animate().cancel()
      if (v.visibility != View.GONE) {
        v.visibility = View.GONE
      }
    }
    if (overlayState == OverlayLifecycleState.SHOWING) {
      overlayState = OverlayLifecycleState.CREATED_HIDDEN
    }
    if (wasShowing && lastHiddenReason != reason) {
      lastHiddenReason = reason
      lastShownReason = null
      FloatingOverlayStatusTracker.logDiagnostic(
        category = FloatingDiagnosticCategory.OVERLAY_VISIBILITY,
        summary = "Overlay hidden ($reason)",
        overlayState = overlayState.name,
      )
    }
  }

  fun updateOverlay(
    prefs: DrxUserPrefs,
    clampPosition: Boolean = false,
    applyHandleStyle: (View, WindowManager.LayoutParams) -> Unit,
  ) {
    val edge = handleView ?: return
    val lp = handleLayoutParams ?: return
    lp.y =
      if (clampPosition) clampY(lp.y)
      else clampY(prefs.floatingPosY)
    applyHandleStyle(edge, lp)
    updateViewLayoutSafely(edge, lp, "update_handle")

    if (isExpanded) {
      val a = prefs.floatingAlpha.sanitizeFinite(0.90f).coerceIn(0.35f, 1f)
      panelBindings?.mainCard?.alpha = a
      panelBindings?.dockContainer?.alpha = a
    }
  }

  fun restoreOverlay(
    reason: String,
    prefs: DrxUserPrefs,
    nowElapsedMs: Long = SystemClock.elapsedRealtime(),
    buildHandleView: (WindowManager.LayoutParams) -> View,
  ): Boolean {
    if (!canDrawOverlaysProvider()) return false

    if (isHandleHealthy()) {
      return showOverlay(reason, prefs, buildHandleView)
    }

    if (recoveryAttempts >= MAX_RECOVERY_ATTEMPTS) {
      return false
    }

    val backoff = RECOVERY_BACKOFF_MS[recoveryAttempts.coerceIn(0, RECOVERY_BACKOFF_MS.lastIndex)]
    if (lastRecoveryAttemptElapsedMs > 0L && (nowElapsedMs - lastRecoveryAttemptElapsedMs) < backoff) {
      return false
    }

    recoveryAttempts++
    lastRecoveryAttemptElapsedMs = nowElapsedMs
    handleView = null
    handleLayoutParams = null
    handleUnexpectedlyDetached = false
    overlayState = OverlayLifecycleState.DESTROYED

    FloatingOverlayStatusTracker.updateStatus(
      status = FloatingOverlayStatus.RECOVERING,
      message = "Recovering detached overlay (#$recoveryAttempts: $reason)",
      isRecovery = true,
      category = FloatingDiagnosticCategory.RECOVERY,
      overlayState = overlayState.name,
    )
    return showOverlay("recovered:$reason", prefs, buildHandleView)
  }

  fun expandPanel(
    prefs: DrxUserPrefs,
    createBackdropAndBindings: () -> Pair<FrameLayout, ControlIsland2Bindings>,
    onAttachSuccess: (ControlIsland2Bindings) -> Unit,
  ): Boolean {
    if (isExpanded || overlayState != OverlayLifecycleState.SHOWING || !canDrawOverlaysProvider()) {
      return false
    }
    isExpanded = true
    handleView?.visibility = View.GONE

    val (backdrop, bindings) = createBackdropAndBindings()
    panelBackdrop = backdrop
    panelBindings = bindings

    val winParams =
      WindowManager.LayoutParams(
        WindowManager.LayoutParams.MATCH_PARENT,
        WindowManager.LayoutParams.MATCH_PARENT,
        overlayWindowType(),
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
        PixelFormat.TRANSLUCENT,
      )

    if (!addViewSafely(backdrop, winParams, "expand_control_center")) {
      isExpanded = false
      panelBackdrop = null
      panelBindings = null
      if (overlayState == OverlayLifecycleState.SHOWING && !suppressHandleForScreenshot) {
        handleView?.visibility = View.VISIBLE
      }
      return false
    }

    onAttachSuccess(bindings)

    val useAnim = prefs.animationsEnabled && prefs.animationIntensity != com.example.data.model.AnimationIntensity.OFF
    val speed = prefs.floatingAnimationSpeed.sanitizeFinite(1f).coerceIn(0.5f, 1.5f)
    if (useAnim) {
      val isRight = prefs.floatingEdgeSide == 1
      val slideOffset = if (isRight) dp(72).toFloat() else -dp(72).toFloat()
      val bgDur = (160f / speed).toLong().coerceIn(80L, 300L)
      val cardDur = (220f / speed).toLong().coerceIn(100L, 400L)
      bindings.rootAssembly.translationX = slideOffset
      bindings.rootAssembly.alpha = 0f
      backdrop.animate().alpha(1f).setDuration(bgDur).start()
      bindings.rootAssembly.animate()
        .translationX(0f)
        .alpha(1f)
        .setDuration(cardDur)
        .setInterpolator(OvershootInterpolator(0.55f))
        .start()
    } else {
      backdrop.alpha = 1f
      bindings.rootAssembly.translationX = 0f
      bindings.rootAssembly.alpha = 1f
    }

    return true
  }

  fun collapsePanel(
    immediate: Boolean = false,
    keepHandleHidden: Boolean = false,
    prefs: DrxUserPrefs = DrxUserPrefs(),
  ) {
    val shouldShowHandle = !keepHandleHidden && overlayState == OverlayLifecycleState.SHOWING && !suppressHandleForScreenshot
    if (!isExpanded) {
      if (immediate) {
        panelBackdrop?.let {
          it.animate().cancel()
          removeViewSafely(it, "collapse_immediate_cleanup")
        }
        panelBindings?.rootAssembly?.animate()?.cancel()
        panelBindings?.fpsGauge?.stopPulse()
        panelBackdrop = null
        panelBindings = null
      }
      handleView?.visibility = if (shouldShowHandle) View.VISIBLE else View.GONE
      return
    }

    isExpanded = false
    panelBindings?.fpsGauge?.stopPulse()
    val backdrop = panelBackdrop
    val root = panelBindings?.rootAssembly
    val useAnim = !immediate && prefs.animationsEnabled && prefs.animationIntensity != com.example.data.model.AnimationIntensity.OFF

    if (backdrop != null && root != null && useAnim) {
      val isRight = prefs.floatingEdgeSide == 1
      val slideOut = if (isRight) dp(64).toFloat() else -dp(64).toFloat()
      val speed = prefs.floatingAnimationSpeed.sanitizeFinite(1f).coerceIn(0.5f, 1.5f)
      val dur = (140f / speed).toLong().coerceIn(70L, 260L)
      backdrop.animate().alpha(0f).setDuration(dur).start()
      root.animate()
        .translationX(slideOut)
        .alpha(0f)
        .setDuration(dur)
        .setInterpolator(DecelerateInterpolator())
        .withEndAction {
          removeViewSafely(backdrop, "collapse_animated_end")
          if (panelBackdrop === backdrop) {
            panelBackdrop = null
            panelBindings = null
          }
          if (!keepHandleHidden && overlayState == OverlayLifecycleState.SHOWING && !suppressHandleForScreenshot) {
            handleView?.visibility = View.VISIBLE
          }
        }
        .start()
    } else {
      backdrop?.animate()?.cancel()
      root?.animate()?.cancel()
      backdrop?.let { removeViewSafely(it, "collapse_immediate") }
      panelBackdrop = null
      panelBindings = null
      handleView?.visibility = if (shouldShowHandle) View.VISIBLE else View.GONE
    }
  }

  fun destroyOverlay(reason: String) {
    val hadAnyView = handleView != null || panelBackdrop != null || overlayState != OverlayLifecycleState.DESTROYED
    suppressHandleForScreenshot = false
    collapsePanel(immediate = true, keepHandleHidden = true)
    handleView?.let {
      it.animate().cancel()
      isRemovingHandleIntentionally = true
      removeViewSafely(it, "destroy_handle")
      isRemovingHandleIntentionally = false
    }
    handleView = null
    handleLayoutParams = null
    handleUnexpectedlyDetached = false
    currentEdgeSide = -1
    currentTriggerStyle = null
    recoveryAttempts = 0
    lastRecoveryAttemptElapsedMs = 0L
    lastShownReason = null
    lastHiddenReason = null
    overlayState = OverlayLifecycleState.DESTROYED
    if (hadAnyView) {
      FloatingOverlayStatusTracker.logDiagnostic(
        category = FloatingDiagnosticCategory.OVERLAY_VISIBILITY,
        summary = "Overlay destroyed ($reason)",
        overlayState = overlayState.name,
      )
    }
  }

  fun clampY(requestedY: Int): Int {
    val screenH = context.resources.displayMetrics.heightPixels.coerceAtLeast(dp(320))
    val minY = dp(48)
    val maxY = (screenH - dp(116)).coerceAtLeast(minY + dp(24))
    return requestedY.coerceIn(minY, maxY)
  }

  fun clampPanelPositionX(requestedX: Int): Int {
    val screenW = context.resources.displayMetrics.widthPixels.coerceAtLeast(dp(320))
    return requestedX.coerceIn(0, (screenW - dp(80)).coerceAtLeast(0))
  }

  fun updateViewLayoutSafely(view: View, params: WindowManager.LayoutParams, tag: String = "update_layout"): Boolean {
    return try {
      if (!view.isAttachedToWindow) return false
      windowManager.updateViewLayout(view, params)
      true
    } catch (t: Throwable) {
      FloatingOverlayStatusTracker.logDiagnostic(
        category = FloatingDiagnosticCategory.WINDOW_MANAGER,
        summary = "WindowManager updateViewLayout failed ($tag)",
        detail = "${t.javaClass.simpleName}: ${t.message.orEmpty()}",
        overlayState = overlayState.name,
        isWindowError = true,
      )
      false
    }
  }

  private fun addViewSafely(view: View, params: WindowManager.LayoutParams, tag: String): Boolean {
    return try {
      if (!canDrawOverlaysProvider()) return false
      windowManager.addView(view, params)
      true
    } catch (t: Throwable) {
      FloatingOverlayStatusTracker.logDiagnostic(
        category = FloatingDiagnosticCategory.WINDOW_MANAGER,
        summary = "WindowManager addView failed ($tag)",
        detail = "${t.javaClass.simpleName}: ${t.message.orEmpty()}",
        overlayState = overlayState.name,
        isWindowError = true,
      )
      false
    }
  }

  private fun removeViewSafely(view: View, tag: String) {
    try {
      if (view.isAttachedToWindow) {
        windowManager.removeView(view)
      }
    } catch (t: Throwable) {
      FloatingOverlayStatusTracker.logDiagnostic(
        category = FloatingDiagnosticCategory.WINDOW_MANAGER,
        summary = "WindowManager removeView ignored ($tag)",
        detail = "${t.javaClass.simpleName}: ${t.message.orEmpty()}",
        overlayState = overlayState.name,
        isWindowError = true,
      )
    }
  }

  private fun overlayWindowType(): Int =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
    } else {
      @Suppress("DEPRECATION") WindowManager.LayoutParams.TYPE_PHONE
    }

  private fun dp(v: Int): Int =
    TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), context.resources.displayMetrics).safeRoundToInt(v)
}
