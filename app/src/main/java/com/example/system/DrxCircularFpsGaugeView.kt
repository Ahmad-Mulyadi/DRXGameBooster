package com.example.system

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.SweepGradient
import android.util.TypedValue
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.view.animation.LinearInterpolator
import androidx.core.graphics.toColorInt
import androidx.core.view.isVisible
import kotlin.math.min

class DrxCircularFpsGaugeView(context: Context) : View(context) {

  private val trackPaint =
    Paint(Paint.ANTI_ALIAS_FLAG).apply {
      style = Paint.Style.STROKE
      color = "#172232".toColorInt()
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
      color = "#F4F7FC".toColorInt()
      typeface = DrxOverlayFonts.manropeBold(context)
    }

  private val labelPaint =
    Paint(Paint.ANTI_ALIAS_FLAG).apply {
      textAlign = Paint.Align.CENTER
      color = "#22D3EE".toColorInt()
      typeface = DrxOverlayFonts.interSemiBold(context)
    }

  private val innerFillPaint =
    Paint(Paint.ANTI_ALIAS_FLAG).apply {
      style = Paint.Style.FILL
      color = "#080C14".toColorInt()
    }

  private val ringRimPaint =
    Paint(Paint.ANTI_ALIAS_FLAG).apply {
      style = Paint.Style.STROKE
      strokeWidth = dp(1f)
      color = "#27364A".toColorInt()
    }

  private val arcRect = RectF()
  private var cachedSweepGradient: SweepGradient? = null
  private var cachedCenterX: Float = 0f
  private var cachedCenterY: Float = 0f

  private var valueNormalColor: Int = "#F4F7FC".toColorInt()
  private var valueNaColor: Int = "#DCE4EF".toColorInt()
  private var labelNormalColor: Int = "#22D3EE".toColorInt()
  private var sweepStartColor: Int = "#1677FF".toColorInt()
  private var sweepEndColor: Int = "#22D3EE".toColorInt()

  private var displayText: String = "N/A"
  private var subLabel: String = "UI FPS"
  private var targetProgressFraction: Float = 0f
  private var renderedProgressFraction: Float = 0f
  private var isPausedState: Boolean = false
  private var pulsePhase: Float = 0f
  private var pulseAnimator: ValueAnimator? = null
  private var progressAnimator: ValueAnimator? = null
  private var animationsAllowed: Boolean = true

  fun applyThemeColors(
    innerBg: Int,
    track: Int,
    rim: Int,
    valueColor: Int,
    naValueColor: Int,
    labelColor: Int,
    sweepStart: Int,
    sweepEnd: Int,
  ) {
    innerFillPaint.color = innerBg
    trackPaint.color = track
    ringRimPaint.color = rim
    valueNormalColor = valueColor
    valueNaColor = naValueColor
    labelNormalColor = labelColor
    sweepStartColor = sweepStart
    sweepEndColor = sweepEnd
    if (width > 0 && height > 0) {
      cachedSweepGradient =
        SweepGradient(
          cachedCenterX,
          cachedCenterY,
          intArrayOf(sweepStartColor, sweepEndColor, sweepStartColor),
          null,
        )
    } else {
      cachedSweepGradient = null
    }
    invalidate()
  }

  fun updateTelemetry(
    fpsValue: Float?,
    targetMaxFps: Float,
    monitoringActive: Boolean,
    animationsEnabled: Boolean,
  ) {
    animationsAllowed = animationsEnabled
    isPausedState = !monitoringActive
    val newFraction: Float
    if (!monitoringActive) {
      displayText = "PAUSED"
      subLabel = "MONITOR"
      newFraction = 0f
      stopPulse()
    } else if (fpsValue == null || !fpsValue.isFinite() || fpsValue <= 0f) {
      displayText = "N/A"
      subLabel = "UI FPS"
      newFraction = 0.08f
    } else {
      val rounded = fpsValue.safeRoundToInt(0).coerceIn(1, 240)
      displayText = rounded.toString()
      subLabel = "UI FPS"
      val denom = targetMaxFps.coerceAtLeast(60f)
      newFraction = (fpsValue / denom).coerceIn(0.08f, 1f)
      if (animationsAllowed && isAttachedToWindow && isVisible) {
        startPulse()
      } else {
        stopPulse()
      }
    }
    animateProgressTo(newFraction)
  }

  private fun animateProgressTo(nextFraction: Float) {
    val clamped = nextFraction.coerceIn(0f, 1f)
    if ((clamped - targetProgressFraction).let { kotlin.math.abs(it) < 0.005f } && progressAnimator == null) {
      renderedProgressFraction = clamped
      invalidate()
      return
    }
    targetProgressFraction = clamped
    if (!animationsAllowed || !isAttachedToWindow || !isVisible) {
      progressAnimator?.cancel()
      progressAnimator = null
      renderedProgressFraction = clamped
      invalidate()
      return
    }
    val startVal = renderedProgressFraction
    progressAnimator?.cancel()
    progressAnimator =
      ValueAnimator.ofFloat(startVal, clamped).apply {
        duration = 280L
        interpolator = DecelerateInterpolator()
        addUpdateListener { anim ->
          renderedProgressFraction = (anim.animatedValue as Float).coerceIn(0f, 1f)
          invalidate()
        }
        start()
      }
  }

  fun setAnimationsAllowed(allowed: Boolean) {
    animationsAllowed = allowed
    if (!allowed || isPausedState || !isVisible) {
      stopPulse()
      progressAnimator?.cancel()
      progressAnimator = null
      renderedProgressFraction = targetProgressFraction
    } else if (isAttachedToWindow) {
      startPulse()
    }
    invalidate()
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
    progressAnimator?.cancel()
    progressAnimator = null
  }

  override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
    super.onSizeChanged(w, h, oldw, oldh)
    if (w > 0 && h > 0) {
      cachedCenterX = w / 2f
      cachedCenterY = h / 2f
      cachedSweepGradient =
        SweepGradient(
          cachedCenterX,
          cachedCenterY,
          intArrayOf(sweepStartColor, sweepEndColor, sweepStartColor),
          null,
        )
    } else {
      cachedSweepGradient = null
    }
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
    if (animationsAllowed && !isPausedState && isVisible) {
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
    val radius = (diameter / 2f).coerceAtLeast(dp(12f))
    arcRect.set(cx - radius, cy - radius, cx + radius, cy + radius)

    canvas.drawCircle(cx, cy, radius, innerFillPaint)
    canvas.drawCircle(cx, cy, radius + stroke * 0.52f, ringRimPaint)
    canvas.drawArc(arcRect, 0f, 360f, false, trackPaint)

    if (!isPausedState && renderedProgressFraction > 0f) {
      val sweep = 360f * renderedProgressFraction
      val glowAlpha = (210 + (45f * kotlin.math.sin(pulsePhase * 6.283)).toInt()).coerceIn(180, 255)
      arcPaint.shader = cachedSweepGradient
      arcPaint.alpha = glowAlpha
      canvas.drawArc(arcRect, -90f, sweep, false, arcPaint)
    } else {
      arcPaint.shader = null
      arcPaint.color = "#FFB020".toColorInt()
      arcPaint.alpha = 195
      canvas.drawArc(arcRect, -90f, 110f, false, arcPaint)
    }

    val isTextOnly = displayText == "PAUSED" || displayText == "N/A"
    valuePaint.textSize = sp(if (isTextOnly) 13.5f else 22f)
    valuePaint.color =
      when {
        isPausedState -> "#FFB020".toColorInt()
        displayText == "N/A" -> valueNaColor
        else -> valueNormalColor
      }
    labelPaint.textSize = sp(9.5f)
    labelPaint.color = if (isPausedState) "#8492A6".toColorInt() else labelNormalColor

    canvas.drawText(displayText, cx, cy + dp(4f), valuePaint)
    canvas.drawText(subLabel, cx, cy + dp(18f), labelPaint)
  }

  private fun dp(v: Float): Float =
    TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, resources.displayMetrics)

  private fun sp(v: Float): Float =
    TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, v, resources.displayMetrics)
}
