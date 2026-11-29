package com.example.system

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.SweepGradient
import android.util.TypedValue
import android.view.View
import android.view.animation.LinearInterpolator
import androidx.core.graphics.toColorInt
import kotlin.math.min

class DrxCircularFpsGaugeView(context: Context) : View(context) {

  private val trackPaint =
    Paint(Paint.ANTI_ALIAS_FLAG).apply {
      style = Paint.Style.STROKE
      color = "#1A2333".toColorInt()
      strokeCap = Paint.Cap.ROUND
    }

  private val arcPaint =
    Paint(Paint.ANTI_ALIAS_FLAG).apply {
      style = Paint.Style.STROKE
      strokeCap = Paint.Cap.ROUND
    }

  private val valuePaint =
    Paint(Paint.ANTI_ALIAS_FLAG).apply {
      textAlign = Paint.Align.CENTER
      color = "#F5F8FF".toColorInt()
      typeface = DrxOverlayFonts.manropeBold(context)
    }

  private val labelPaint =
    Paint(Paint.ANTI_ALIAS_FLAG).apply {
      textAlign = Paint.Align.CENTER
      color = "#15D9FF".toColorInt()
      typeface = DrxOverlayFonts.interSemiBold(context)
    }

  private val innerFillPaint =
    Paint(Paint.ANTI_ALIAS_FLAG).apply {
      style = Paint.Style.FILL
      color = "#080C14".toColorInt()
    }

  private val arcRect = RectF()
  private var displayText: String = "N/A"
  private var subLabel: String = "FPS"
  private var progressFraction: Float = 0f
  private var isPausedState: Boolean = false
  private var pulsePhase: Float = 0f
  private var pulseAnimator: ValueAnimator? = null
  private var animationsAllowed: Boolean = true

  fun updateTelemetry(
    fpsValue: Float?,
    targetMaxFps: Float,
    monitoringActive: Boolean,
    animationsEnabled: Boolean,
  ) {
    animationsAllowed = animationsEnabled
    isPausedState = !monitoringActive
    if (!monitoringActive) {
      displayText = "PAUSED"
      subLabel = "MONITOR"
      progressFraction = 0f
      stopPulse()
    } else if (fpsValue == null || !fpsValue.isFinite() || fpsValue <= 0f) {
      displayText = "N/A"
      subLabel = "FPS"
      progressFraction = 0.08f
    } else {
      val rounded = fpsValue.safeRoundToInt(0).coerceIn(1, 240)
      displayText = rounded.toString()
      subLabel = "UI FPS"
      val denom = targetMaxFps.coerceAtLeast(60f)
      progressFraction = (fpsValue / denom).coerceIn(0.08f, 1f)
      if (animationsAllowed && isAttachedToWindow && visibility == VISIBLE) {
        startPulse()
      } else {
        stopPulse()
      }
    }
    invalidate()
  }

  fun setAnimationsAllowed(allowed: Boolean) {
    animationsAllowed = allowed
    if (!allowed || isPausedState || visibility != VISIBLE) {
      stopPulse()
    } else if (isAttachedToWindow) {
      startPulse()
    }
  }

  private fun startPulse() {
    if (pulseAnimator != null || !animationsAllowed || isPausedState) return
    pulseAnimator =
      ValueAnimator.ofFloat(0f, 1f).apply {
        duration = 2600L
        repeatCount = ValueAnimator.INFINITE
        interpolator = LinearInterpolator()
        addUpdateListener {
          pulsePhase = it.animatedFraction
          invalidate()
        }
        start()
      }
  }

  fun stopPulse() {
    pulseAnimator?.cancel()
    pulseAnimator = null
  }

  override fun onVisibilityChanged(changedView: View, visibility: Int) {
    super.onVisibilityChanged(changedView, visibility)
    if (visibility != VISIBLE) {
      stopPulse()
    } else if (animationsAllowed && !isPausedState && isAttachedToWindow) {
      startPulse()
    }
  }

  override fun onAttachedToWindow() {
    super.onAttachedToWindow()
    if (animationsAllowed && !isPausedState && visibility == VISIBLE) {
      startPulse()
    }
  }

  override fun onDetachedFromWindow() {
    stopPulse()
    super.onDetachedFromWindow()
  }

  override fun onDraw(canvas: Canvas) {
    super.onDraw(canvas)
    val w = width.toFloat()
    val h = height.toFloat()
    if (w <= 0f || h <= 0f) return

    val stroke = dp(6f)
    trackPaint.strokeWidth = stroke
    arcPaint.strokeWidth = stroke

    val diameter = min(w, h) - stroke * 2f - dp(4f)
    val cx = w / 2f
    val cy = h / 2f
    val radius = diameter / 2f
    arcRect.set(cx - radius, cy - radius, cx + radius, cy + radius)

    canvas.drawCircle(cx, cy, radius, innerFillPaint)
    canvas.drawArc(arcRect, 0f, 360f, false, trackPaint)

    if (!isPausedState && progressFraction > 0f) {
      val sweep = 360f * progressFraction
      val glowAlpha = (210 + (45f * kotlin.math.sin(pulsePhase * 6.283)).toInt()).coerceIn(180, 255)
      arcPaint.shader =
        SweepGradient(
          cx,
          cy,
          intArrayOf("#087BFF".toColorInt(), "#15D9FF".toColorInt(), "#087BFF".toColorInt()),
          null,
        )
      arcPaint.alpha = glowAlpha
      canvas.drawArc(arcRect, -90f, sweep, false, arcPaint)
    } else {
      arcPaint.shader = null
      arcPaint.color = "#FFB020".toColorInt()
      arcPaint.alpha = 190
      canvas.drawArc(arcRect, -90f, 110f, false, arcPaint)
    }

    val isTextOnly = displayText == "PAUSED" || displayText == "N/A"
    valuePaint.textSize = sp(if (isTextOnly) 13.5f else 22f)
    valuePaint.color =
      when {
        isPausedState -> "#FFB020".toColorInt()
        displayText == "N/A" -> "#DCE5F2".toColorInt()
        else -> "#F5F8FF".toColorInt()
      }
    labelPaint.textSize = sp(9.5f)
    labelPaint.color = if (isPausedState) "#929EAF".toColorInt() else "#15D9FF".toColorInt()

    canvas.drawText(displayText, cx, cy + dp(4f), valuePaint)
    canvas.drawText(subLabel, cx, cy + dp(18f), labelPaint)
  }

  private fun dp(v: Float): Float =
    TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, resources.displayMetrics)

  private fun sp(v: Float): Float =
    TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, v, resources.displayMetrics)
}
